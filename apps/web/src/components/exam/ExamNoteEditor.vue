<script setup lang="ts">
import { PAPER_EXAM_TEXT } from '../../constants/papers'
import { MAX_NOTE_LENGTH } from '../../utils/examMarks'

withDefaults(
  defineProps<{
    top: number
    left: number
    text: string
    testId?: string
  }>(),
  { testId: 'note-editor' },
)

const emit = defineEmits<{
  'update:text': [value: string]
  save: []
  cancel: []
}>()

function onInput(event: Event): void {
  emit('update:text', (event.target as HTMLTextAreaElement).value)
}
</script>

<template>
  <div
    class="exam-note-editor"
    :style="{ top: `${top}px`, left: `${left}px` }"
    :data-testid="testId"
    @mouseup.stop
    @keyup.stop
    @click.stop
  >
    <textarea
      class="exam-note-editor__input"
      :value="text"
      :maxlength="MAX_NOTE_LENGTH"
      :placeholder="PAPER_EXAM_TEXT.notePlaceholder"
      :aria-label="PAPER_EXAM_TEXT.notePlaceholder"
      data-testid="note-input"
      @input="onInput"
      @keydown.esc.prevent="emit('cancel')"
    />
    <div class="exam-note-editor__actions">
      <button
        type="button"
        class="exam-note-editor__save"
        :disabled="text.trim() === ''"
        data-testid="note-save"
        @click="emit('save')"
      >
        {{ PAPER_EXAM_TEXT.noteSave }}
      </button>
      <button
        type="button"
        class="exam-note-editor__cancel"
        data-testid="note-cancel"
        @click="emit('cancel')"
      >
        {{ PAPER_EXAM_TEXT.cancelAction }}
      </button>
    </div>
  </div>
</template>

<style scoped>
.exam-note-editor {
  position: fixed;
  z-index: 75;
  display: grid;
  gap: 0.45rem;
  width: min(18rem, 92vw);
  padding: 0.55rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
  transform: translate(-50%, -100%);
}

.exam-note-editor__input {
  width: 100%;
  min-height: 4.5rem;
  padding: 0.45rem 0.55rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-size: 0.86rem;
  line-height: 1.5;
  resize: vertical;
}

.exam-note-editor__actions {
  display: flex;
  gap: 0.35rem;
  justify-content: flex-end;
}

.exam-note-editor__save,
.exam-note-editor__cancel {
  padding: 0.32rem 0.65rem;
  border-radius: var(--radius-sm);
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
}

.exam-note-editor__save {
  background: var(--color-primary);
  border: 1px solid var(--color-primary);
  color: var(--color-surface);
}

.exam-note-editor__save:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.exam-note-editor__cancel {
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  color: var(--color-text);
}
</style>
