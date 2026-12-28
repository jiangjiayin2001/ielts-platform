<script setup lang="ts">
import { CONTENT_TEXT, contentQuestionTypeLabel } from '../../constants/contentAdmin'
import AppButton from '../AppButton.vue'

withDefaults(
  defineProps<{
    questionId: string
    number: number
    type: string
    prompt: string
    showExtract?: boolean
    extracting?: boolean
    disabled?: boolean
  }>(),
  {
    showExtract: false,
    extracting: false,
    disabled: false,
  },
)

const emit = defineEmits<{
  edit: []
  extract: []
  delete: []
}>()
</script>

<template>
  <div class="question-row" :data-question-id="questionId" data-testid="content-question-row">
    <span class="question-row__number" data-testid="question-row-number">{{ number }}</span>
    <span class="question-row__type" data-testid="question-row-type">
      {{ contentQuestionTypeLabel(type) }}
    </span>
    <span class="question-row__prompt" data-testid="question-row-prompt">{{ prompt }}</span>
    <span class="question-row__actions">
      <AppButton
        type="button"
        variant="secondary"
        class="question-row__button"
        :disabled="disabled"
        data-testid="question-row-edit"
        @click="emit('edit')"
      >
        {{ CONTENT_TEXT.questionEdit }}
      </AppButton>
      <AppButton
        v-if="showExtract"
        type="button"
        variant="secondary"
        class="question-row__button"
        :loading="extracting"
        :disabled="disabled || extracting"
        data-testid="question-row-extract"
        @click="emit('extract')"
      >
        {{ extracting ? CONTENT_TEXT.extractButtonLoading : CONTENT_TEXT.questionExtract }}
      </AppButton>
      <AppButton
        type="button"
        variant="secondary"
        class="question-row__button"
        :disabled="disabled"
        data-testid="question-row-delete"
        @click="emit('delete')"
      >
        {{ CONTENT_TEXT.questionDelete }}
      </AppButton>
    </span>
  </div>
</template>

<style scoped>
.question-row {
  display: grid;
  grid-template-columns: 48px 96px minmax(0, 1fr) auto;
  gap: var(--space-3);
  align-items: center;
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--color-border);
  border-radius: 10px;
  background: var(--color-surface);
}

.question-row:hover {
  background: var(--color-primary-soft);
}

.question-row__number {
  color: var(--color-text-muted);
  font-size: 13px;
  font-weight: 700;
  text-align: center;
}

.question-row__type {
  overflow: hidden;
  color: var(--color-text-muted);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.question-row__prompt {
  min-width: 0;
  overflow: hidden;
  color: var(--color-text);
  font-size: 14px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.question-row__actions {
  display: inline-flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
  justify-content: flex-end;
}

.question-row__button {
  width: auto;
  min-height: 32px;
  padding: 0.25rem 0.6rem;
  font-size: 13px;
}

@media (max-width: 1023px) {
  .question-row {
    grid-template-columns: 48px 96px minmax(0, 1fr);
  }

  .question-row__actions {
    grid-column: 1 / -1;
    justify-content: flex-start;
  }
}
</style>
