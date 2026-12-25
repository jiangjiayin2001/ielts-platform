<script setup lang="ts">
import { computed } from 'vue'

import type { AdminPaperPart, AdminPaperQuestion } from '../../api/types'
import { CONTENT_TEXT, contentSkillLabel } from '../../constants/contentAdmin'
import AppButton from '../AppButton.vue'
import ContentQuestionRow from './ContentQuestionRow.vue'
import { questionPromptExcerpt } from '../../utils/adminContentQuestion'

const props = withDefaults(
  defineProps<{
    part: AdminPaperPart
    extractingQuestionId?: string
    disabled?: boolean
  }>(),
  {
    extractingQuestionId: '',
    disabled: false,
  },
)

const emit = defineEmits<{
  editPart: [part: AdminPaperPart]
  deletePart: [part: AdminPaperPart]
  editQuestion: [part: AdminPaperPart, question: AdminPaperQuestion]
  extractQuestion: [part: AdminPaperPart, question: AdminPaperQuestion]
  deleteQuestion: [part: AdminPaperPart, question: AdminPaperQuestion]
  addQuestionManual: [part: AdminPaperPart]
  pickFromBank: [part: AdminPaperPart]
}>()

const sortedQuestions = computed<AdminPaperQuestion[]>(() =>
  [...props.part.questions].sort((a, b) => a.number - b.number),
)

const questionCount = computed(() => sortedQuestions.value.length)

const partHeader = computed(() =>
  CONTENT_TEXT.partHeader(
    props.part.partOrder,
    contentSkillLabel(props.part.skill),
    questionCount.value,
  ),
)
</script>

<template>
  <article class="part-card" data-testid="part-card">
    <header class="part-card__head">
      <div class="part-card__heading">
        <p class="part-card__eyebrow" data-testid="part-card-header">{{ partHeader }}</p>
        <h3 class="part-card__title" data-testid="part-card-title">{{ part.title }}</h3>
      </div>
      <div class="part-card__actions">
        <AppButton
          type="button"
          variant="secondary"
          class="part-card__button"
          :disabled="disabled"
          data-testid="part-edit-button"
          @click="emit('editPart', part)"
        >
          {{ CONTENT_TEXT.partEdit }}
        </AppButton>
        <AppButton
          type="button"
          variant="secondary"
          class="part-card__button"
          :disabled="disabled"
          data-testid="part-delete-button"
          @click="emit('deletePart', part)"
        >
          {{ CONTENT_TEXT.partDelete }}
        </AppButton>
      </div>
    </header>

    <p v-if="part.instructions" class="part-card__line" data-testid="part-instructions">
      <span class="part-card__label">{{ CONTENT_TEXT.partInstructionsLabel }}：</span>
      {{ part.instructions }}
    </p>
    <p v-if="part.passageText" class="part-card__passage" data-testid="part-passage">
      {{ part.passageText }}
    </p>
    <div v-if="part.audioUrl" class="part-card__audio">
      <span class="part-card__label">{{ CONTENT_TEXT.partAudioLabel }}</span>
      <audio
        class="part-card__audio-player"
        controls
        preload="metadata"
        :src="part.audioUrl"
        data-testid="part-audio-player"
      ></audio>
    </div>

    <details class="part-card__questions" open data-testid="part-questions">
      <summary class="part-card__questions-summary" data-testid="part-questions-summary">
        {{ CONTENT_TEXT.partQuestionsLabel(questionCount) }}
      </summary>
      <p
        v-if="sortedQuestions.length === 0"
        class="part-card__empty"
        data-testid="part-questions-empty"
      >
        {{ CONTENT_TEXT.partEmptyQuestions }}
      </p>
      <ul v-else class="part-card__question-list">
        <li v-for="question in sortedQuestions" :key="question.id">
          <ContentQuestionRow
            :question-id="question.id"
            :number="question.number"
            :type="question.type"
            :prompt="questionPromptExcerpt(question)"
            show-extract
            :extracting="extractingQuestionId === question.id"
            :disabled="disabled"
            @edit="emit('editQuestion', part, question)"
            @extract="emit('extractQuestion', part, question)"
            @delete="emit('deleteQuestion', part, question)"
          />
        </li>
      </ul>
      <div class="part-card__foot">
        <AppButton
          type="button"
          variant="secondary"
          class="part-card__button"
          :disabled="disabled"
          data-testid="part-add-question-manual"
          @click="emit('addQuestionManual', part)"
        >
          + {{ CONTENT_TEXT.addQuestionManual }}
        </AppButton>
        <AppButton
          type="button"
          variant="secondary"
          class="part-card__button"
          :disabled="disabled"
          data-testid="part-pick-question-bank"
          @click="emit('pickFromBank', part)"
        >
          + {{ CONTENT_TEXT.addQuestionFromBank }}
        </AppButton>
      </div>
    </details>
  </article>
</template>

<style scoped>
.part-card {
  display: grid;
  gap: var(--space-3);
  padding: 16px;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.part-card__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: flex-start;
  justify-content: space-between;
}

.part-card__heading {
  display: grid;
  gap: var(--space-1);
  min-width: 0;
}

.part-card__eyebrow {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 13px;
  font-weight: 600;
}

.part-card__title {
  margin: 0;
  font-size: 1rem;
  line-height: 1.4;
}

.part-card__actions {
  display: inline-flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.part-card__line {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 13px;
  line-height: 1.6;
}

.part-card__label {
  color: var(--color-text-subtle);
  font-size: 13px;
  font-weight: 600;
}

.part-card__passage {
  margin: 0;
  padding: var(--space-3);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 13px;
  line-height: 1.7;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.part-card__audio {
  display: grid;
  gap: var(--space-1);
}

.part-card__audio-player {
  width: 100%;
  height: 30px;
}

.part-card__questions {
  display: grid;
  gap: var(--space-2);
}

.part-card__questions-summary {
  color: var(--color-text);
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
}

.part-card__empty {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 13px;
}

.part-card__question-list {
  display: grid;
  gap: var(--space-2);
  margin: 0;
  padding: 0;
  list-style: none;
}

.part-card__foot {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  padding-top: var(--space-1);
}

.part-card__button {
  width: auto;
  min-height: 32px;
  padding: 0.25rem 0.7rem;
  font-size: 13px;
}

@media (max-width: 520px) {
  .part-card__actions {
    width: 100%;
  }
}
</style>
