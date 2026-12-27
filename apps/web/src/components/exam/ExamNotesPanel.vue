<script setup lang="ts">
import { ref } from 'vue'

import { PAPER_EXAM_TEXT } from '../../constants/papers'
import type { TextNote } from '../../utils/examMarks'

withDefaults(
  defineProps<{
    title: string
    notes: TextNote[]
    emptyText: string
    panelTestId?: string
  }>(),
  { panelTestId: 'notes-drawer' },
)

const emit = defineEmits<{
  close: []
  jump: [note: TextNote]
  remove: [noteId: string]
  clear: []
}>()

const confirmingClear = ref(false)

function requestClear(): void {
  confirmingClear.value = true
}

function confirmClear(): void {
  confirmingClear.value = false
  emit('clear')
}

function cancelClear(): void {
  confirmingClear.value = false
}
</script>

<template>
  <aside
    class="exam-notes"
    role="dialog"
    aria-label="我的笔记"
    :data-testid="panelTestId"
    @mouseup.stop
    @keyup.stop
    @click.stop
  >
    <header class="exam-notes__header">
      <h2 class="exam-notes__title">{{ title }}</h2>
      <button
        type="button"
        class="exam-notes__close"
        aria-label="关闭笔记"
        data-testid="notes-close"
        @click="emit('close')"
      >
        ×
      </button>
    </header>
    <p v-if="notes.length === 0" class="exam-notes__empty" data-testid="notes-empty">
      {{ emptyText }}
    </p>
    <ul v-else class="exam-notes__list">
      <li v-for="note in notes" :key="note.id" class="exam-notes__item" data-testid="note-item">
        <button
          type="button"
          class="exam-notes__jump"
          data-testid="note-jump"
          @click="emit('jump', note)"
        >
          <span class="exam-notes__anchor">“{{ note.anchorText }}”</span>
          <span class="exam-notes__text">{{ note.text }}</span>
          <span
            v-if="note.questionNumber !== undefined"
            class="exam-notes__question"
            data-testid="note-question"
          >
            第 {{ note.questionNumber }} 题
          </span>
        </button>
        <button
          type="button"
          class="exam-notes__delete"
          data-testid="note-delete"
          @click="emit('remove', note.id)"
        >
          {{ PAPER_EXAM_TEXT.notesDelete }}
        </button>
      </li>
    </ul>
    <div class="exam-notes__footer">
      <template v-if="!confirmingClear">
        <button
          type="button"
          class="exam-notes__clear"
          :disabled="notes.length === 0"
          data-testid="notes-clear-all"
          @click="requestClear"
        >
          {{ PAPER_EXAM_TEXT.notesClearAll }}
        </button>
      </template>
      <template v-else>
        <button
          type="button"
          class="exam-notes__clear exam-notes__clear--confirm"
          data-testid="notes-clear-confirm"
          @click="confirmClear"
        >
          {{ PAPER_EXAM_TEXT.notesClearConfirm }}
        </button>
        <button
          type="button"
          class="exam-notes__cancel-clear"
          data-testid="notes-clear-cancel"
          @click="cancelClear"
        >
          {{ PAPER_EXAM_TEXT.cancelAction }}
        </button>
      </template>
    </div>
  </aside>
</template>

<style scoped>
.exam-notes {
  position: fixed;
  top: calc(var(--app-shell-height) + 56px);
  right: 0;
  bottom: 0;
  z-index: 65;
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
  width: min(22rem, 92vw);
  padding: 0.85rem;
  background: var(--color-surface);
  border-left: 1px solid var(--color-border);
  box-shadow: var(--shadow-card);
  overflow-y: auto;
}

.exam-notes__header {
  display: flex;
  gap: 0.5rem;
  align-items: center;
  justify-content: space-between;
}

.exam-notes__title {
  margin: 0;
  font-size: 1rem;
}

.exam-notes__close {
  width: 1.8rem;
  height: 1.8rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 1rem;
  cursor: pointer;
}

.exam-notes__empty {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.86rem;
  line-height: 1.6;
}

.exam-notes__list {
  display: grid;
  gap: 0.55rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.exam-notes__item {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 0.5rem;
  align-items: start;
  padding: 0.65rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.exam-notes__jump {
  display: grid;
  gap: 0.25rem;
  min-width: 0;
  padding: 0;
  background: transparent;
  border: 0;
  color: inherit;
  text-align: left;
  cursor: pointer;
}

.exam-notes__anchor {
  color: var(--color-text-subtle);
  font-size: 0.78rem;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.exam-notes__text {
  color: var(--color-text);
  font-size: 0.88rem;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.exam-notes__question {
  justify-self: start;
  padding: 0.1rem 0.45rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.76rem;
  font-weight: 700;
}

.exam-notes__delete,
.exam-notes__clear,
.exam-notes__cancel-clear {
  padding: 0.3rem 0.55rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.78rem;
  font-weight: 600;
  cursor: pointer;
}

.exam-notes__clear--confirm {
  background: var(--color-danger);
  border-color: var(--color-danger);
  color: var(--color-surface);
}

.exam-notes__footer {
  display: flex;
  gap: 0.45rem;
  justify-content: flex-end;
  margin-top: auto;
}

.exam-notes__clear:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

@media (max-width: 899px) {
  .exam-notes {
    top: calc(var(--app-shell-height) + 56px);
    width: min(24rem, 100vw);
  }
}
</style>
