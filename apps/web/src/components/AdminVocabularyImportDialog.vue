<script setup lang="ts">
import { ref, useId, watch } from 'vue'

import { ADMIN_VOCAB_TEXT } from '../constants/vocabularyAdmin'
import AppButton from './AppButton.vue'

const props = withDefaults(
  defineProps<{
    open: boolean
    loading?: boolean
    error?: string
  }>(),
  {
    loading: false,
    error: '',
  },
)

const emit = defineEmits<{
  close: []
  submit: [raw: string]
}>()

const textareaId = useId()
const rawText = ref('')

watch(
  () => props.open,
  (open) => {
    if (open) rawText.value = ''
  },
)

function onSubmit(): void {
  if (props.loading) return
  emit('submit', rawText.value)
}
</script>

<template>
  <div v-if="open" class="dialog-backdrop" data-testid="vocab-import-dialog">
    <div class="dialog-panel" role="dialog" aria-modal="true" aria-labelledby="vocab-import-title">
      <h2 id="vocab-import-title" class="dialog-title">{{ ADMIN_VOCAB_TEXT.importDialogTitle }}</h2>
      <p class="dialog-description">{{ ADMIN_VOCAB_TEXT.importDialogDescription }}</p>

      <div class="dialog-field">
        <label class="app-field__label" :for="textareaId">
          {{ ADMIN_VOCAB_TEXT.importTextareaLabel }}
        </label>
        <textarea
          :id="textareaId"
          v-model="rawText"
          class="app-field__input import-textarea"
          name="vocabularyImport"
          rows="10"
          :placeholder="ADMIN_VOCAB_TEXT.importPlaceholder"
          data-testid="vocab-import-textarea"
        />
      </div>

      <p v-if="error" class="form-alert" role="alert" data-testid="vocab-import-error">
        {{ error }}
      </p>

      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="vocab-import-cancel"
          :disabled="loading"
          @click="emit('close')"
        >
          {{ ADMIN_VOCAB_TEXT.importCancel }}
        </AppButton>
        <AppButton
          type="button"
          data-testid="vocab-import-submit"
          :loading="loading"
          @click="onSubmit"
        >
          {{ ADMIN_VOCAB_TEXT.importSubmit }}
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
  padding: 1rem;
  background: var(--color-backdrop);
  place-items: center;
}

.dialog-panel {
  display: grid;
  gap: 0.85rem;
  width: min(100%, 38rem);
  max-height: 90vh;
  padding: 1.5rem;
  overflow-y: auto;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.dialog-title {
  margin: 0;
  font-size: 1.15rem;
}

.dialog-description {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.92rem;
  line-height: 1.6;
}

.dialog-field {
  display: grid;
  gap: 0.4rem;
}

.import-textarea {
  min-height: 12rem;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 0.86rem;
  resize: vertical;
}

.dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
  margin-top: 0.35rem;
}
</style>
