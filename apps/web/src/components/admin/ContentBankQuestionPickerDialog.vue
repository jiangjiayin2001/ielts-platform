<script setup lang="ts">
import { ref, useId, watch } from 'vue'

import { addAdminPaperQuestionsFromBank } from '../../api/adminPapers'
import { getQuestionSet } from '../../api/adminPractice'
import { listAdminQuestionSets } from '../../api/adminQuestionSets'
import { ApiClientError } from '../../api/http'
import type { AdminPracticeQuestion, AdminQuestionSetItem } from '../../api/types'
import {
  CONTENT_BANK_PAGE_SIZE,
  CONTENT_TEXT,
  contentQuestionTypeLabel,
  contentSkillLabel,
} from '../../constants/contentAdmin'
import { ERROR_CODES, formatErrorMessage } from '../../constants/errorCodes'
import { questionPromptExcerpt } from '../../utils/adminContentQuestion'
import AppButton from '../AppButton.vue'

const props = defineProps<{
  open: boolean
  paperId: string
  partId: string
}>()

const emit = defineEmits<{
  close: []
  added: [count: number]
}>()

const setId = useId()

const sets = ref<AdminQuestionSetItem[]>([])
const selectedSetId = ref('')
const questions = ref<AdminPracticeQuestion[]>([])
const checkedIds = ref<string[]>([])
const loading = ref(false)
const loadingQuestions = ref(false)
const submitting = ref(false)
const loadFailed = ref(false)
const error = ref('')

function toErrorMessage(caught: unknown): string {
  if (caught instanceof ApiClientError) return formatErrorMessage(caught.code)
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

async function loadSets(): Promise<void> {
  loading.value = true
  loadFailed.value = false
  error.value = ''
  try {
    const data = await listAdminQuestionSets({ limit: CONTENT_BANK_PAGE_SIZE })
    sets.value = data.items
  } catch (caught) {
    sets.value = []
    loadFailed.value = true
    error.value = toErrorMessage(caught)
  } finally {
    loading.value = false
  }
}

watch(
  () => props.open,
  (open) => {
    if (!open) return
    sets.value = []
    selectedSetId.value = ''
    questions.value = []
    checkedIds.value = []
    loadingQuestions.value = false
    submitting.value = false
    loadFailed.value = false
    error.value = ''
    void loadSets()
  },
)

async function loadQuestions(setIdValue: string): Promise<void> {
  loadingQuestions.value = true
  try {
    const detail = await getQuestionSet(setIdValue)
    if (selectedSetId.value !== setIdValue) return
    questions.value = detail.questions
  } catch (caught) {
    if (selectedSetId.value !== setIdValue) return
    questions.value = []
    error.value = toErrorMessage(caught)
  } finally {
    if (selectedSetId.value === setIdValue) loadingQuestions.value = false
  }
}

function onSetSelect(event: Event): void {
  selectedSetId.value = (event.target as HTMLSelectElement).value
  error.value = ''
  checkedIds.value = []
  questions.value = []
  const nextId = selectedSetId.value
  if (!nextId) {
    loadingQuestions.value = false
    return
  }
  void loadQuestions(nextId)
}

function onCancel(): void {
  if (submitting.value) return
  emit('close')
}

async function onConfirm(): Promise<void> {
  if (submitting.value) return
  error.value = ''
  if (!selectedSetId.value || checkedIds.value.length === 0) {
    error.value = CONTENT_TEXT.pickerAtLeastOne
    return
  }
  submitting.value = true
  try {
    const result = await addAdminPaperQuestionsFromBank(props.paperId, props.partId, {
      questionIds: [...checkedIds.value],
      questionSetId: selectedSetId.value,
    })
    emit('added', result.added)
    emit('close')
  } catch (caught) {
    error.value = toErrorMessage(caught)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div v-if="open" class="dialog-backdrop" data-testid="content-question-picker-dialog">
    <div
      class="dialog-panel"
      role="dialog"
      aria-modal="true"
      aria-labelledby="content-question-picker-title"
    >
      <h2 id="content-question-picker-title" class="dialog-title">
        {{ CONTENT_TEXT.pickerTitle }}
      </h2>
      <p class="dialog-description">{{ CONTENT_TEXT.pickerDescription }}</p>

      <p v-if="loading" class="picker-hint" data-testid="picker-loading">
        {{ CONTENT_TEXT.pickerLoading }}
      </p>
      <template v-else>
        <div class="dialog-field">
          <label class="app-field__label" :for="setId">{{ CONTENT_TEXT.pickerSetLabel }}</label>
          <select
            :id="setId"
            :value="selectedSetId"
            class="app-field__input"
            name="questionSetId"
            data-testid="picker-set-select"
            @change="onSetSelect"
          >
            <option value="">{{ CONTENT_TEXT.pickerSetPlaceholder }}</option>
            <option v-for="item in sets" :key="item.id" :value="item.id">
              {{ item.title }}（{{ contentSkillLabel(item.skill) }} · {{ item.questionCount }} 题）
            </option>
          </select>
        </div>

        <p
          v-if="sets.length === 0 && !loadFailed"
          class="picker-hint"
          data-testid="picker-sets-empty"
        >
          {{ CONTENT_TEXT.pickerSetsEmpty }}
        </p>

        <div v-if="selectedSetId" class="dialog-field">
          <span class="app-field__label">{{ CONTENT_TEXT.pickerQuestionsLabel }}</span>
          <p v-if="loadingQuestions" class="picker-hint" data-testid="picker-questions-loading">
            {{ CONTENT_TEXT.pickerLoading }}
          </p>
          <p
            v-else-if="questions.length === 0"
            class="picker-hint"
            data-testid="picker-questions-empty"
          >
            {{ CONTENT_TEXT.pickerQuestionsEmpty }}
          </p>
          <ul v-else class="picker-list">
            <li v-for="question in questions" :key="question.id">
              <label class="picker-row">
                <input
                  v-model="checkedIds"
                  type="checkbox"
                  :value="question.id"
                  data-testid="picker-question-checkbox"
                />
                <span class="picker-row__number">{{ question.seq }}</span>
                <span class="picker-row__type">{{ contentQuestionTypeLabel(question.type) }}</span>
                <span class="picker-row__prompt">{{ questionPromptExcerpt(question) }}</span>
              </label>
            </li>
          </ul>
        </div>
      </template>

      <p v-if="error" class="dialog-alert" role="alert" data-testid="picker-error">
        {{ error }}
      </p>

      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="picker-cancel"
          :disabled="submitting"
          @click="onCancel"
        >
          {{ CONTENT_TEXT.confirmCancel }}
        </AppButton>
        <AppButton
          type="button"
          data-testid="picker-confirm"
          :loading="submitting"
          :disabled="loading"
          @click="onConfirm"
        >
          {{ CONTENT_TEXT.pickerConfirm(checkedIds.length) }}
        </AppButton>
      </div>
    </div>
  </div>
</template>

<style scoped>
.dialog-backdrop {
  position: fixed;
  inset: 0;
  z-index: 40;
  display: grid;
  padding: var(--space-4);
  background: var(--color-backdrop);
  place-items: center;
}

.dialog-panel {
  display: grid;
  gap: var(--space-3);
  width: min(100%, 40rem);
  max-height: 92vh;
  padding: var(--space-6);
  overflow-y: auto;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 12px;
  box-shadow: var(--shadow-card);
}

.dialog-title {
  margin: 0;
  font-size: 1.15rem;
}

.dialog-description {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  line-height: 1.6;
}

.dialog-field {
  display: grid;
  gap: var(--space-2);
}

.picker-hint {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 13px;
}

.picker-list {
  display: grid;
  gap: var(--space-2);
  max-height: 18rem;
  margin: 0;
  padding: 0;
  overflow-y: auto;
  list-style: none;
}

.picker-row {
  display: grid;
  grid-template-columns: auto 2rem 6rem minmax(0, 1fr);
  gap: var(--space-2);
  align-items: center;
  padding: var(--space-2) var(--space-3);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 10px;
  cursor: pointer;
}

.picker-row:hover {
  background: var(--color-primary-soft);
}

.picker-row input {
  accent-color: var(--color-primary);
}

.picker-row__number,
.picker-row__type {
  color: var(--color-text-muted);
  font-size: 13px;
  white-space: nowrap;
}

.picker-row__prompt {
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dialog-alert {
  margin: 0;
  padding: var(--space-2) var(--space-3);
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-sm);
  color: var(--color-danger);
  font-size: 0.86rem;
}

.dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}
</style>
