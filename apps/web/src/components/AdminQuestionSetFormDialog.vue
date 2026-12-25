<script setup lang="ts">
import { computed, reactive, ref, useId, watch } from 'vue'

import type {
  AdminPracticeLevel,
  AdminPracticeSkill,
  AdminQuestionSetDifficulty,
  AdminQuestionSetItem,
  AdminQuestionSetLibraryDetail,
} from '../api/types'
import {
  ADMIN_QUESTION_SET_AUDIO_URL_MAX_LENGTH,
  ADMIN_QUESTION_SET_DIFFICULTIES,
  ADMIN_QUESTION_SET_DIFFICULTY_LABELS,
  ADMIN_QUESTION_SET_INSTRUCTIONS_MAX_LENGTH,
  ADMIN_QUESTION_SET_LEVELS,
  ADMIN_QUESTION_SET_PART_LABEL_MAX_LENGTH,
  ADMIN_QUESTION_SET_PASSAGE_TEXT_MAX_LENGTH,
  ADMIN_QUESTION_SET_SCENES,
  ADMIN_QUESTION_SET_SCENE_MAX_LENGTH,
  ADMIN_QUESTION_SET_SKILLS,
  ADMIN_QUESTION_SET_SKILL_LABELS,
  ADMIN_QUESTION_SET_SORT_MAX,
  ADMIN_QUESTION_SET_SORT_MIN,
  ADMIN_QUESTION_SET_SOURCE_LABEL_MAX_LENGTH,
  ADMIN_QUESTION_SET_TEXT,
  ADMIN_QUESTION_SET_TITLE_MAX_LENGTH,
  type AdminQuestionSetFormValue,
} from '../constants/questionSetsAdmin'
import AppButton from './AppButton.vue'

type AdminQuestionSetFormInitial = Partial<AdminQuestionSetItem> &
  Partial<
    Pick<
      AdminQuestionSetLibraryDetail,
      'level' | 'instructions' | 'passageText' | 'audioUrl' | 'sourceLabel'
    >
  >

const props = withDefaults(
  defineProps<{
    open: boolean
    mode?: 'create' | 'edit'
    initial?: AdminQuestionSetFormInitial | null
    loading?: boolean
    error?: string
    fieldErrors?: Record<string, string>
  }>(),
  {
    mode: 'edit',
    initial: null,
    loading: false,
    error: '',
    fieldErrors: () => ({}),
  },
)

const emit = defineEmits<{
  close: []
  submit: [value: AdminQuestionSetFormValue]
}>()

const titleId = useId()
const skillId = useId()
const levelId = useId()
const sourceLabelId = useId()
const partLabelId = useId()
const sceneId = useId()
const difficultyId = useId()
const publishedId = useId()
const sortOrderId = useId()
const instructionsId = useId()
const passageTextId = useId()
const audioUrlId = useId()

const isCreate = computed(() => props.mode === 'create')

const title = ref('')
const skill = ref<AdminPracticeSkill | ''>('')
const level = ref<AdminPracticeLevel | ''>('')
const sourceLabel = ref('')
const partLabel = ref('')
const scene = ref('')
const difficulty = ref<AdminQuestionSetDifficulty | ''>('')
const published = ref(true)
const sortOrder = ref('0')
const instructions = ref('')
const passageText = ref('')
const audioUrl = ref('')
const localErrors = reactive<Record<string, string>>({})

function fieldError(field: string): string {
  const local = localErrors[field]
  if (local) return local
  return props.fieldErrors[field] ?? ''
}

const titleError = computed(() => fieldError('title'))
const skillError = computed(() => fieldError('skill'))
const levelError = computed(() => fieldError('level'))
const sourceLabelError = computed(() => fieldError('sourceLabel'))
const partLabelError = computed(() => fieldError('partLabel'))
const sceneError = computed(() => fieldError('scene'))
const difficultyError = computed(() => fieldError('difficulty'))
const sortOrderError = computed(() => fieldError('sortOrder'))
const instructionsError = computed(() => fieldError('instructions'))
const passageTextError = computed(() => fieldError('passageText'))
const audioUrlError = computed(() => fieldError('audioUrl'))

watch(
  () => props.open,
  (open) => {
    if (!open) return
    const initial = props.initial
    title.value = initial?.title ?? ''
    skill.value = initial?.skill ?? ''
    level.value = initial?.level ?? ''
    sourceLabel.value = initial?.sourceLabel ?? ''
    partLabel.value = initial?.partLabel ?? ''
    scene.value = initial?.scene ?? ''
    difficulty.value = initial?.difficulty ?? ''
    published.value = initial?.published ?? true
    sortOrder.value = String(initial?.sortOrder ?? 0)
    instructions.value = initial?.instructions ?? ''
    passageText.value = initial?.passageText ?? ''
    audioUrl.value = initial?.audioUrl ?? ''
    for (const key of Object.keys(localErrors)) delete localErrors[key]
  },
)

function clearError(field: string): void {
  delete localErrors[field]
}

function parseSortOrder(raw: string | number): number | null {
  const trimmed = String(raw ?? '').trim()
  if (!/^\d+$/.test(trimmed)) return null
  const value = Number(trimmed)
  if (!Number.isInteger(value)) return null
  if (value < ADMIN_QUESTION_SET_SORT_MIN || value > ADMIN_QUESTION_SET_SORT_MAX) return null
  return value
}

function checkLength(key: string, value: string, max: number, message: string): void {
  if (value.length > max) localErrors[key] = message
}

function onSubmit(): void {
  if (props.loading) return
  for (const key of Object.keys(localErrors)) delete localErrors[key]

  const trimmedTitle = title.value.trim()
  if (!trimmedTitle) localErrors.title = ADMIN_QUESTION_SET_TEXT.titleRequired
  else if (trimmedTitle.length > ADMIN_QUESTION_SET_TITLE_MAX_LENGTH) {
    localErrors.title = ADMIN_QUESTION_SET_TEXT.titleTooLong
  }
  if (isCreate.value) {
    if (!skill.value) localErrors.skill = ADMIN_QUESTION_SET_TEXT.skillRequired
    if (!level.value) localErrors.level = ADMIN_QUESTION_SET_TEXT.levelRequired
  }

  const trimmedSourceLabel = sourceLabel.value.trim()
  const trimmedPartLabel = partLabel.value.trim()
  const trimmedScene = scene.value.trim()
  const trimmedInstructions = instructions.value.trim()
  const trimmedPassageText = passageText.value.trim()
  const trimmedAudioUrl = audioUrl.value.trim()

  checkLength(
    'sourceLabel',
    trimmedSourceLabel,
    ADMIN_QUESTION_SET_SOURCE_LABEL_MAX_LENGTH,
    ADMIN_QUESTION_SET_TEXT.sourceLabelTooLong,
  )
  checkLength(
    'partLabel',
    trimmedPartLabel,
    ADMIN_QUESTION_SET_PART_LABEL_MAX_LENGTH,
    ADMIN_QUESTION_SET_TEXT.partLabelTooLong,
  )
  checkLength(
    'scene',
    trimmedScene,
    ADMIN_QUESTION_SET_SCENE_MAX_LENGTH,
    ADMIN_QUESTION_SET_TEXT.sceneTooLong,
  )
  checkLength(
    'instructions',
    trimmedInstructions,
    ADMIN_QUESTION_SET_INSTRUCTIONS_MAX_LENGTH,
    ADMIN_QUESTION_SET_TEXT.instructionsTooLong,
  )
  checkLength(
    'passageText',
    trimmedPassageText,
    ADMIN_QUESTION_SET_PASSAGE_TEXT_MAX_LENGTH,
    ADMIN_QUESTION_SET_TEXT.passageTextTooLong,
  )
  checkLength(
    'audioUrl',
    trimmedAudioUrl,
    ADMIN_QUESTION_SET_AUDIO_URL_MAX_LENGTH,
    ADMIN_QUESTION_SET_TEXT.audioUrlTooLong,
  )

  const parsedSort = parseSortOrder(sortOrder.value)
  if (parsedSort === null) localErrors.sortOrder = ADMIN_QUESTION_SET_TEXT.sortOrderInvalid

  if (Object.keys(localErrors).length > 0 || parsedSort === null) return

  emit('submit', {
    title: trimmedTitle,
    skill: skill.value,
    level: level.value,
    sourceLabel: trimmedSourceLabel,
    partLabel: trimmedPartLabel,
    scene: trimmedScene,
    difficulty: difficulty.value,
    published: published.value,
    sortOrder: parsedSort,
    instructions: trimmedInstructions,
    passageText: trimmedPassageText,
    audioUrl: trimmedAudioUrl,
  })
}
</script>

<template>
  <div v-if="open" class="dialog-backdrop" data-testid="question-set-form-dialog">
    <div
      class="dialog-panel"
      role="dialog"
      aria-modal="true"
      aria-labelledby="question-set-form-title"
    >
      <div>
        <p class="auth-eyebrow">
          {{
            isCreate
              ? ADMIN_QUESTION_SET_TEXT.dialogCreateEyebrow
              : ADMIN_QUESTION_SET_TEXT.dialogEyebrow
          }}
        </p>
        <h2 id="question-set-form-title" class="dialog-title">
          {{
            isCreate
              ? ADMIN_QUESTION_SET_TEXT.dialogCreateTitle
              : ADMIN_QUESTION_SET_TEXT.dialogTitle
          }}
        </h2>
        <p class="dialog-description">
          {{
            isCreate
              ? ADMIN_QUESTION_SET_TEXT.dialogCreateDescription
              : ADMIN_QUESTION_SET_TEXT.dialogDescription
          }}
        </p>
      </div>

      <div class="dialog-columns">
        <section class="dialog-column" :aria-label="ADMIN_QUESTION_SET_TEXT.sectionBasic">
          <h3 class="dialog-section-title">{{ ADMIN_QUESTION_SET_TEXT.sectionBasic }}</h3>

          <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(titleError) }">
            <label class="app-field__label" :for="titleId">
              {{ ADMIN_QUESTION_SET_TEXT.formTitle }}
              <span aria-hidden="true">*</span>
            </label>
            <input
              :id="titleId"
              v-model="title"
              class="app-field__input"
              type="text"
              name="title"
              :maxlength="ADMIN_QUESTION_SET_TITLE_MAX_LENGTH"
              :aria-invalid="Boolean(titleError)"
              :placeholder="ADMIN_QUESTION_SET_TEXT.formTitlePlaceholder"
              data-testid="qs-title-input"
              @input="clearError('title')"
            />
            <p v-if="titleError" class="app-field__error" role="alert" data-testid="qs-title-error">
              {{ titleError }}
            </p>
          </div>

          <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(skillError) }">
            <label class="app-field__label" :for="skillId">
              {{ ADMIN_QUESTION_SET_TEXT.formSkill }}
              <span v-if="isCreate" aria-hidden="true">*</span>
            </label>
            <select
              :id="skillId"
              v-model="skill"
              class="app-field__input"
              name="skill"
              :disabled="!isCreate"
              :aria-invalid="Boolean(skillError)"
              data-testid="qs-skill-select"
              @change="clearError('skill')"
            >
              <option value="">{{ ADMIN_QUESTION_SET_TEXT.formSkillPlaceholder }}</option>
              <option v-for="item in ADMIN_QUESTION_SET_SKILLS" :key="item" :value="item">
                {{ ADMIN_QUESTION_SET_SKILL_LABELS[item] }}
              </option>
            </select>
            <p v-if="!isCreate" class="app-field__hint" data-testid="qs-skill-locked-hint">
              {{ ADMIN_QUESTION_SET_TEXT.formSkillLockedHint }}
            </p>
            <p
              v-if="!isCreate && initial?.paperTitle"
              class="app-field__hint"
              data-testid="qs-paper-hint"
            >
              {{ ADMIN_QUESTION_SET_TEXT.formPaperHint(initial.paperTitle) }}
            </p>
            <p v-if="skillError" class="app-field__error" role="alert" data-testid="qs-skill-error">
              {{ skillError }}
            </p>
          </div>

          <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(levelError) }">
            <label class="app-field__label" :for="levelId">
              {{ ADMIN_QUESTION_SET_TEXT.formLevel }}
              <span v-if="isCreate" aria-hidden="true">*</span>
            </label>
            <select
              :id="levelId"
              v-model="level"
              class="app-field__input"
              name="level"
              :aria-invalid="Boolean(levelError)"
              data-testid="qs-level-select"
              @change="clearError('level')"
            >
              <option value="">{{ ADMIN_QUESTION_SET_TEXT.formLevelPlaceholder }}</option>
              <option v-for="item in ADMIN_QUESTION_SET_LEVELS" :key="item" :value="item">
                {{ item }}
              </option>
            </select>
            <p v-if="levelError" class="app-field__error" role="alert" data-testid="qs-level-error">
              {{ levelError }}
            </p>
          </div>

          <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(sourceLabelError) }">
            <label class="app-field__label" :for="sourceLabelId">
              {{ ADMIN_QUESTION_SET_TEXT.formSourceLabel }}
            </label>
            <input
              :id="sourceLabelId"
              v-model="sourceLabel"
              class="app-field__input"
              type="text"
              name="sourceLabel"
              :maxlength="ADMIN_QUESTION_SET_SOURCE_LABEL_MAX_LENGTH"
              :aria-invalid="Boolean(sourceLabelError)"
              :placeholder="ADMIN_QUESTION_SET_TEXT.formSourceLabelPlaceholder"
              data-testid="qs-source-label-input"
              @input="clearError('sourceLabel')"
            />
            <p class="app-field__hint">{{ ADMIN_QUESTION_SET_TEXT.formSourceLabelHint }}</p>
            <p
              v-if="sourceLabelError"
              class="app-field__error"
              role="alert"
              data-testid="qs-source-label-error"
            >
              {{ sourceLabelError }}
            </p>
          </div>

          <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(partLabelError) }">
            <label class="app-field__label" :for="partLabelId">
              {{ ADMIN_QUESTION_SET_TEXT.formPartLabel }}
            </label>
            <input
              :id="partLabelId"
              v-model="partLabel"
              class="app-field__input"
              type="text"
              name="partLabel"
              :maxlength="ADMIN_QUESTION_SET_PART_LABEL_MAX_LENGTH"
              :aria-invalid="Boolean(partLabelError)"
              :placeholder="ADMIN_QUESTION_SET_TEXT.formPartLabelPlaceholder"
              data-testid="qs-part-label-input"
              @input="clearError('partLabel')"
            />
            <p
              v-if="partLabelError"
              class="app-field__error"
              role="alert"
              data-testid="qs-part-label-error"
            >
              {{ partLabelError }}
            </p>
          </div>

          <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(sceneError) }">
            <label class="app-field__label" :for="sceneId">
              {{ ADMIN_QUESTION_SET_TEXT.formScene }}
            </label>
            <select
              :id="sceneId"
              v-model="scene"
              class="app-field__input"
              name="scene"
              :aria-invalid="Boolean(sceneError)"
              data-testid="qs-scene-select"
              @change="clearError('scene')"
            >
              <option value="">{{ ADMIN_QUESTION_SET_TEXT.formScenePlaceholder }}</option>
              <option v-for="item in ADMIN_QUESTION_SET_SCENES" :key="item" :value="item">
                {{ item }}
              </option>
            </select>
            <p v-if="sceneError" class="app-field__error" role="alert" data-testid="qs-scene-error">
              {{ sceneError }}
            </p>
          </div>

          <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(difficultyError) }">
            <label class="app-field__label" :for="difficultyId">
              {{ ADMIN_QUESTION_SET_TEXT.formDifficulty }}
            </label>
            <select
              :id="difficultyId"
              v-model="difficulty"
              class="app-field__input"
              name="difficulty"
              :aria-invalid="Boolean(difficultyError)"
              data-testid="qs-difficulty-select"
            >
              <option value="">{{ ADMIN_QUESTION_SET_TEXT.formDifficultyPlaceholder }}</option>
              <option v-for="item in ADMIN_QUESTION_SET_DIFFICULTIES" :key="item" :value="item">
                {{ ADMIN_QUESTION_SET_DIFFICULTY_LABELS[item] }}
              </option>
            </select>
            <p
              v-if="difficultyError"
              class="app-field__error"
              role="alert"
              data-testid="qs-difficulty-error"
            >
              {{ difficultyError }}
            </p>
          </div>

          <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(sortOrderError) }">
            <label class="app-field__label" :for="sortOrderId">
              {{ ADMIN_QUESTION_SET_TEXT.formSortOrder }}
            </label>
            <input
              :id="sortOrderId"
              v-model="sortOrder"
              class="app-field__input"
              type="number"
              name="sortOrder"
              :min="ADMIN_QUESTION_SET_SORT_MIN"
              :max="ADMIN_QUESTION_SET_SORT_MAX"
              step="1"
              :aria-invalid="Boolean(sortOrderError)"
              :placeholder="ADMIN_QUESTION_SET_TEXT.formSortOrderPlaceholder"
              data-testid="qs-sort-input"
              @input="clearError('sortOrder')"
            />
            <p
              v-if="sortOrderError"
              class="app-field__error"
              role="alert"
              data-testid="qs-sort-error"
            >
              {{ sortOrderError }}
            </p>
          </div>

          <div class="dialog-field">
            <label class="switch-label" :for="publishedId">
              <input
                :id="publishedId"
                v-model="published"
                class="switch-input"
                type="checkbox"
                role="switch"
                name="published"
                data-testid="qs-published-switch"
              />
              <span class="switch-text">{{ ADMIN_QUESTION_SET_TEXT.formPublished }}</span>
            </label>
            <p class="switch-hint" data-testid="qs-published-hint">
              {{ ADMIN_QUESTION_SET_TEXT.formPublishedHint }}
            </p>
          </div>
        </section>

        <section class="dialog-column" :aria-label="ADMIN_QUESTION_SET_TEXT.sectionContent">
          <h3 class="dialog-section-title">{{ ADMIN_QUESTION_SET_TEXT.sectionContent }}</h3>

          <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(instructionsError) }">
            <label class="app-field__label" :for="instructionsId">
              {{ ADMIN_QUESTION_SET_TEXT.formInstructions }}
            </label>
            <textarea
              :id="instructionsId"
              v-model="instructions"
              class="app-field__input dialog-textarea"
              name="instructions"
              rows="3"
              :aria-invalid="Boolean(instructionsError)"
              :placeholder="ADMIN_QUESTION_SET_TEXT.formInstructionsPlaceholder"
              data-testid="qs-instructions-input"
              @input="clearError('instructions')"
            ></textarea>
            <p
              v-if="instructionsError"
              class="app-field__error"
              role="alert"
              data-testid="qs-instructions-error"
            >
              {{ instructionsError }}
            </p>
          </div>

          <div
            v-if="skill === 'READING'"
            class="dialog-field"
            :class="{ 'app-field--invalid': Boolean(passageTextError) }"
          >
            <label class="app-field__label" :for="passageTextId">
              {{ ADMIN_QUESTION_SET_TEXT.formPassageText }}
            </label>
            <p class="app-field__hint" data-testid="qs-passage-text-hint">
              {{ ADMIN_QUESTION_SET_TEXT.formPassageTextHint }}
            </p>
            <textarea
              :id="passageTextId"
              v-model="passageText"
              class="app-field__input dialog-textarea"
              name="passageText"
              rows="8"
              :aria-invalid="Boolean(passageTextError)"
              :placeholder="ADMIN_QUESTION_SET_TEXT.formPassageTextPlaceholder"
              data-testid="qs-passage-text-input"
              @input="clearError('passageText')"
            ></textarea>
            <p
              v-if="passageTextError"
              class="app-field__error"
              role="alert"
              data-testid="qs-passage-text-error"
            >
              {{ passageTextError }}
            </p>
          </div>

          <div
            v-if="skill === 'LISTENING'"
            class="dialog-field"
            :class="{ 'app-field--invalid': Boolean(audioUrlError) }"
          >
            <label class="app-field__label" :for="audioUrlId">
              {{ ADMIN_QUESTION_SET_TEXT.formAudioUrl }}
            </label>
            <input
              :id="audioUrlId"
              v-model="audioUrl"
              class="app-field__input"
              type="text"
              name="audioUrl"
              :aria-invalid="Boolean(audioUrlError)"
              :placeholder="ADMIN_QUESTION_SET_TEXT.formAudioUrlPlaceholder"
              data-testid="qs-audio-url-input"
              @input="clearError('audioUrl')"
            />
            <p class="app-field__hint">{{ ADMIN_QUESTION_SET_TEXT.formAudioUrlHint }}</p>
            <p
              v-if="audioUrlError"
              class="app-field__error"
              role="alert"
              data-testid="qs-audio-url-error"
            >
              {{ audioUrlError }}
            </p>
          </div>
        </section>
      </div>

      <p v-if="error" class="form-alert" role="alert" data-testid="qs-form-error">
        {{ error }}
      </p>

      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="qs-form-cancel"
          :disabled="loading"
          @click="emit('close')"
        >
          {{ ADMIN_QUESTION_SET_TEXT.formCancel }}
        </AppButton>
        <AppButton type="button" data-testid="qs-form-submit" :loading="loading" @click="onSubmit">
          {{
            isCreate ? ADMIN_QUESTION_SET_TEXT.formCreateSubmit : ADMIN_QUESTION_SET_TEXT.formSubmit
          }}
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
  gap: 0.9rem;
  width: min(100%, 58rem);
  max-height: 90vh;
  padding: 1.5rem;
  overflow-y: auto;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.dialog-title {
  margin: 0.25rem 0 0;
  font-size: 1.15rem;
}

.dialog-description {
  margin: 0.35rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.92rem;
  line-height: 1.6;
}

.dialog-columns {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 1.25rem;
}

.dialog-column {
  display: grid;
  gap: 0.75rem;
  align-content: start;
}

.dialog-section-title {
  margin: 0;
  font-size: 0.98rem;
}

.dialog-field {
  display: grid;
  gap: 0.4rem;
}

.dialog-textarea {
  min-height: 6rem;
  resize: vertical;
}

.switch-label {
  display: inline-flex;
  gap: 0.6rem;
  align-items: center;
  min-height: 44px;
  cursor: pointer;
}

.switch-input {
  width: 1.15rem;
  height: 1.15rem;
  accent-color: var(--color-primary);
}

.switch-text {
  font-size: 0.95rem;
  font-weight: 600;
}

.switch-hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.84rem;
}

.dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
  margin-top: 0.35rem;
}

@media (max-width: 768px) {
  .dialog-columns {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
