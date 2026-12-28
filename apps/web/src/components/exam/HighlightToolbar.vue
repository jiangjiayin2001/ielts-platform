<script setup lang="ts">
import { PAPER_EXAM_TEXT } from '../../constants/papers'

withDefaults(
  defineProps<{
    visible: boolean
    x: number
    y: number
    toolbarTestId?: string
  }>(),
  { visible: false, x: 0, y: 0, toolbarTestId: 'highlight-toolbar' },
)

const emit = defineEmits<{
  highlight: []
  note: []
  cancel: []
}>()
</script>

<template>
  <div
    v-if="visible"
    class="highlight-toolbar"
    role="toolbar"
    :aria-label="PAPER_EXAM_TEXT.highlightToolbarLabel"
    :data-testid="toolbarTestId"
    :style="{ left: `${x}px`, top: `${y}px` }"
    @mousedown.prevent
  >
    <button
      type="button"
      class="highlight-toolbar__button"
      data-testid="highlight-button"
      @click="emit('highlight')"
    >
      {{ PAPER_EXAM_TEXT.highlightButton }}
    </button>
    <button
      type="button"
      class="highlight-toolbar__button"
      data-testid="note-button"
      @click="emit('note')"
    >
      {{ PAPER_EXAM_TEXT.noteButton }}
    </button>
    <button
      type="button"
      class="highlight-toolbar__button highlight-toolbar__button--muted"
      data-testid="highlight-cancel-button"
      @click="emit('cancel')"
    >
      {{ PAPER_EXAM_TEXT.cancelAction }}
    </button>
  </div>
</template>

<style scoped>
.highlight-toolbar {
  position: fixed;
  z-index: 70;
  display: inline-flex;
  gap: 0.25rem;
  padding: 0.25rem;
  background: var(--color-exam-header);
  border-radius: var(--radius-sm);
  box-shadow: var(--shadow-card);
  transform: translate(-50%, -100%);
}

.highlight-toolbar__button {
  padding: 0.3rem 0.6rem;
  background: transparent;
  border: 0;
  border-radius: calc(var(--radius-sm) - 0.15rem);
  color: var(--color-exam-bar-text);
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
}

.highlight-toolbar__button:hover {
  background: rgba(255, 255, 255, 0.14);
}

.highlight-toolbar__button--muted {
  color: var(--color-exam-bar-muted);
}
</style>
