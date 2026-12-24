<script setup lang="ts">
import { computed, reactive, ref, useId, watch } from 'vue'

import type {
  AdminPracticeLevel,
  AdminPracticeLicenseStatus,
  AdminPracticeSkill,
  CreateAdminQuestionSetRequest,
} from '../api/types'
import {
  ADMIN_AUDIO_URL_MAX_LENGTH,
  ADMIN_LEVELS,
  ADMIN_LEVEL_LABELS,
  ADMIN_LICENSE_STATUSES,
  ADMIN_LICENSE_STATUS_LABELS,
  ADMIN_PRACTICE_TEXT,
  ADMIN_PRACTICE_TITLE_MAX_LENGTH,
  ADMIN_SKILLS,
  ADMIN_SKILL_LABELS,
} from '../constants/practiceAdmin'
import AppButton from './AppButton.vue'

const props = withDefaults(
  defineProps<{
    open: boolean
    loading?: boolean
    error?: string
    fieldErrors?: Record<string, string>
  }>(),
  {
    loading: false,
    error: '',
    fieldErrors: () => ({}),
  },
)

const emit = defineEmits<{
  close: []
  submit: [payload: CreateAdminQuestionSetRequest]
}>()

const titleId = useId()
const skillId = useId()
const levelId = useId()
const statusId = useId()
const audioUrlId = useId()

const title = ref('')
const skill = ref<AdminPracticeSkill | ''>('')
const level = ref<AdminPracticeLevel | ''>('')
const licenseStatus = ref<AdminPracticeLicenseStatus>('UNRATED')
const audioUrl = ref('')
const localErrors = reactive<Record<string, string>>({})

const titleError = computed(() => localErrors.title ?? props.fieldErrors.title ?? '')
const skillError = computed(() => localErrors.skill ?? props.fieldErrors.skill ?? '')
const levelError = computed(() => localErrors.level ?? props.fieldErrors.level ?? '')
const statusError = computed(
  () => localErrors.licenseStatus ?? props.fieldErrors.licenseStatus ?? '',
)
const audioUrlError = computed(() => localErrors.audioUrl ?? props.fieldErrors.audioUrl ?? '')

watch(
  () => props.open,
  (open) => {
    if (!open) return
    title.value = ''
    skill.value = ''
    level.value = ''
    licenseStatus.value = 'UNRATED'
    audioUrl.value = ''
    delete localErrors.title
    delete localErrors.skill
    delete localErrors.level
    delete localErrors.licenseStatus
    delete localErrors.audioUrl
  },
)

function clearError(field: string): void {
  delete localErrors[field]
}

function onSubmit(): void {
  if (props.loading) return
  delete localErrors.title
  delete localErrors.skill
  delete localErrors.level
  delete localErrors.audioUrl

  const trimmedTitle = title.value.trim()
  if (!trimmedTitle) {
    localErrors.title = ADMIN_PRACTICE_TEXT.titleRequired
  } else if (trimmedTitle.length > ADMIN_PRACTICE_TITLE_MAX_LENGTH) {
    localErrors.title = ADMIN_PRACTICE_TEXT.titleTooLong
  }
  if (!skill.value) localErrors.skill = ADMIN_PRACTICE_TEXT.skillRequired
  if (!level.value) localErrors.level = ADMIN_PRACTICE_TEXT.levelRequired
  const trimmedAudioUrl = audioUrl.value.trim()
  if (trimmedAudioUrl.length > ADMIN_AUDIO_URL_MAX_LENGTH) {
    localErrors.audioUrl = ADMIN_PRACTICE_TEXT.audioUrlTooLong
  }

  if (localErrors.title || localErrors.skill || localErrors.level || localErrors.audioUrl) {
    return
  }
  if (!trimmedTitle || !skill.value || !level.value) return

  const payload: CreateAdminQuestionSetRequest = {
    title: trimmedTitle,
    skill: skill.value,
    level: level.value,
  }
  // 未标注是接口默认值，不额外发送，提交内容只包含管理员明确填写的信息。
  if (licenseStatus.value !== 'UNRATED') {
    payload.licenseStatus = licenseStatus.value
  }
  if (skill.value === 'LISTENING' && trimmedAudioUrl) {
    payload.audioUrl = trimmedAudioUrl
  }
  emit('submit', payload)
}
</script>

<template>
  <div v-if="open" class="dialog-backdrop" data-testid="create-set-dialog">
    <div class="dialog-panel" role="dialog" aria-modal="true" aria-labelledby="create-set-title">
      <h2 id="create-set-title" class="dialog-title">新建题目集</h2>
      <p class="dialog-description">填好基础信息后即可创建，随后可以为它添加题目。</p>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(titleError) }">
        <label class="app-field__label" :for="titleId">
          标题
          <span aria-hidden="true">*</span>
        </label>
        <input
          :id="titleId"
          v-model="title"
          class="app-field__input"
          type="text"
          name="title"
          :maxlength="ADMIN_PRACTICE_TITLE_MAX_LENGTH"
          placeholder="例如：阅读真题精练 A"
          :aria-invalid="Boolean(titleError)"
          data-testid="create-set-title-input"
          @input="clearError('title')"
        />
        <p v-if="titleError" class="app-field__error" role="alert" data-testid="create-title-error">
          {{ titleError }}
        </p>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(skillError) }">
        <label class="app-field__label" :for="skillId">
          技能
          <span aria-hidden="true">*</span>
        </label>
        <select
          :id="skillId"
          v-model="skill"
          class="app-field__input"
          name="skill"
          :aria-invalid="Boolean(skillError)"
          data-testid="create-set-skill"
          @change="clearError('skill')"
        >
          <option value="">请选择技能</option>
          <option v-for="item in ADMIN_SKILLS" :key="item" :value="item">
            {{ ADMIN_SKILL_LABELS[item] }}
          </option>
        </select>
        <p v-if="skillError" class="app-field__error" role="alert" data-testid="create-skill-error">
          {{ skillError }}
        </p>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(levelError) }">
        <label class="app-field__label" :for="levelId">
          等级
          <span aria-hidden="true">*</span>
        </label>
        <select
          :id="levelId"
          v-model="level"
          class="app-field__input"
          name="level"
          :aria-invalid="Boolean(levelError)"
          data-testid="create-set-level"
          @change="clearError('level')"
        >
          <option value="">请选择等级</option>
          <option v-for="item in ADMIN_LEVELS" :key="item" :value="item">
            {{ ADMIN_LEVEL_LABELS[item] }}
          </option>
        </select>
        <p v-if="levelError" class="app-field__error" role="alert" data-testid="create-level-error">
          {{ levelError }}
        </p>
      </div>

      <div
        v-if="skill === 'LISTENING'"
        class="dialog-field"
        :class="{ 'app-field--invalid': Boolean(audioUrlError) }"
      >
        <label class="app-field__label" :for="audioUrlId">
          {{ ADMIN_PRACTICE_TEXT.audioUrlLabel }}
        </label>
        <input
          :id="audioUrlId"
          v-model="audioUrl"
          class="app-field__input"
          type="text"
          name="audioUrl"
          :maxlength="ADMIN_AUDIO_URL_MAX_LENGTH"
          :aria-invalid="Boolean(audioUrlError)"
          :placeholder="ADMIN_PRACTICE_TEXT.audioUrlPlaceholder"
          data-testid="create-set-audio-url"
          @input="clearError('audioUrl')"
        />
        <p class="app-field__hint">{{ ADMIN_PRACTICE_TEXT.audioUrlHint }}</p>
        <p
          v-if="audioUrlError"
          class="app-field__error"
          role="alert"
          data-testid="create-audio-url-error"
        >
          {{ audioUrlError }}
        </p>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(statusError) }">
        <label class="app-field__label" :for="statusId">许可状态</label>
        <select
          :id="statusId"
          v-model="licenseStatus"
          class="app-field__input"
          name="licenseStatus"
          :aria-invalid="Boolean(statusError)"
          data-testid="create-set-status"
        >
          <option v-for="item in ADMIN_LICENSE_STATUSES" :key="item" :value="item">
            {{ ADMIN_LICENSE_STATUS_LABELS[item] }}
          </option>
        </select>
        <p
          v-if="statusError"
          class="app-field__error"
          role="alert"
          data-testid="create-status-error"
        >
          {{ statusError }}
        </p>
      </div>

      <p v-if="error" class="form-alert" role="alert" data-testid="create-set-error">
        {{ error }}
      </p>

      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="create-set-cancel"
          :disabled="loading"
          @click="emit('close')"
        >
          取消
        </AppButton>
        <AppButton
          type="button"
          data-testid="create-set-submit"
          :loading="loading"
          @click="onSubmit"
        >
          确认创建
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
  width: min(100%, 30rem);
  padding: 1.5rem;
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

.dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
  margin-top: 0.35rem;
}
</style>
