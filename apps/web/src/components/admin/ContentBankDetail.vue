<script setup lang="ts">
import { computed } from 'vue'

import type { AdminPracticeQuestion, AdminQuestionSetLibraryDetail } from '../../api/types'
import { CONTENT_TEXT, contentSkillLabel } from '../../constants/contentAdmin'
import { questionPromptExcerpt } from '../../utils/adminContentQuestion'
import AppButton from '../AppButton.vue'
import ContentQuestionRow from './ContentQuestionRow.vue'

const props = defineProps<{
  detail: AdminQuestionSetLibraryDetail
  questions: AdminPracticeQuestion[]
}>()

const emit = defineEmits<{
  editMeta: []
  deleteSet: []
  editQuestion: [question: AdminPracticeQuestion]
  deleteQuestion: [question: AdminPracticeQuestion]
  addQuestion: []
}>()

const sortedQuestions = computed<AdminPracticeQuestion[]>(() =>
  [...props.questions].sort((a, b) => a.seq - b.seq),
)

const questionCount = computed(() => sortedQuestions.value.length)
</script>

<template>
  <div class="bank-detail" data-testid="bank-detail">
    <header class="bank-detail__head">
      <div class="bank-detail__heading">
        <h2 class="bank-detail__title" data-testid="bank-detail-title">{{ detail.title }}</h2>
        <p class="bank-detail__meta" data-testid="bank-detail-meta">
          <span>{{
            CONTENT_TEXT.bankSummary(contentSkillLabel(detail.skill), questionCount)
          }}</span>
          <span>{{ CONTENT_TEXT.bankLevelLabel }}：{{ detail.level }}</span>
        </p>
      </div>
      <div class="bank-detail__actions">
        <AppButton
          type="button"
          variant="secondary"
          class="bank-detail__button"
          data-testid="bank-edit-meta-button"
          @click="emit('editMeta')"
        >
          {{ CONTENT_TEXT.bankEditMeta }}
        </AppButton>
        <AppButton
          type="button"
          variant="secondary"
          class="bank-detail__button"
          data-testid="bank-delete-set-button"
          @click="emit('deleteSet')"
        >
          {{ CONTENT_TEXT.bankDeleteSet }}
        </AppButton>
      </div>
    </header>

    <p v-if="detail.instructions" class="bank-detail__line" data-testid="bank-instructions">
      <span class="bank-detail__label">{{ CONTENT_TEXT.bankInstructionsLabel }}：</span>
      {{ detail.instructions }}
    </p>
    <p v-if="detail.passageText" class="bank-detail__passage" data-testid="bank-passage">
      {{ detail.passageText }}
    </p>
    <audio
      v-if="detail.audioUrl"
      class="bank-detail__audio"
      controls
      preload="metadata"
      :src="detail.audioUrl"
      data-testid="bank-audio-player"
    ></audio>

    <section class="bank-detail__questions">
      <div class="bank-detail__questions-head">
        <h3 class="bank-detail__section-title">
          {{ CONTENT_TEXT.partQuestionsLabel(questionCount) }}
        </h3>
        <AppButton
          type="button"
          class="bank-detail__button"
          data-testid="bank-add-question-button"
          @click="emit('addQuestion')"
        >
          + {{ CONTENT_TEXT.addQuestionManual }}
        </AppButton>
      </div>
      <p
        v-if="sortedQuestions.length === 0"
        class="bank-detail__empty"
        data-testid="bank-questions-empty"
      >
        {{ CONTENT_TEXT.bankQuestionsEmpty }}
      </p>
      <ul v-else class="bank-detail__question-list">
        <li v-for="question in sortedQuestions" :key="question.id">
          <ContentQuestionRow
            :question-id="question.id"
            :number="question.seq"
            :type="question.type"
            :prompt="questionPromptExcerpt(question)"
            @edit="emit('editQuestion', question)"
            @delete="emit('deleteQuestion', question)"
          />
        </li>
      </ul>
    </section>
  </div>
</template>

<style scoped>
.bank-detail {
  display: grid;
  gap: var(--space-4);
}

.bank-detail__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: flex-start;
  justify-content: space-between;
  padding: 16px;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.bank-detail__heading {
  display: grid;
  gap: var(--space-1);
  min-width: 0;
}

.bank-detail__title {
  margin: 0;
  font-size: 1.2rem;
  line-height: 1.4;
}

.bank-detail__meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2) var(--space-4);
  margin: 0;
  color: var(--color-text-muted);
  font-size: 13px;
}

.bank-detail__actions {
  display: inline-flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.bank-detail__button {
  width: auto;
  min-height: 32px;
  padding: 0.25rem 0.7rem;
  font-size: 13px;
}

.bank-detail__line {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 13px;
  line-height: 1.6;
}

.bank-detail__label {
  color: var(--color-text-subtle);
  font-weight: 600;
}

.bank-detail__passage {
  margin: 0;
  padding: var(--space-3);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  font-size: 13px;
  line-height: 1.7;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.bank-detail__audio {
  width: 100%;
  height: 30px;
}

.bank-detail__questions {
  display: grid;
  gap: var(--space-3);
  padding: 16px;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.bank-detail__questions-head {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  justify-content: space-between;
}

.bank-detail__section-title {
  margin: 0;
  font-size: 1rem;
}

.bank-detail__empty {
  margin: 0;
  padding: var(--space-4);
  color: var(--color-text-muted);
  font-size: 13px;
  text-align: center;
  background: var(--color-surface-muted);
  border: 1px dashed var(--color-border);
  border-radius: var(--radius-sm);
}

.bank-detail__question-list {
  display: grid;
  gap: var(--space-2);
  margin: 0;
  padding: 0;
  list-style: none;
}
</style>
