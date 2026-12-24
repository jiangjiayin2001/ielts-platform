<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'

import type { StudentStatus } from '../api/types'
import {
  STUDENT_STATUS_ACTIVE,
  STUDENT_STATUS_SUSPENDED,
  SUSPEND_REASON_MAX_LENGTH,
} from '../constants/admin'
import AppButton from './AppButton.vue'

export interface StudentStatusTarget {
  id: string
  displayName: string
  status: StudentStatus
}

const props = withDefaults(
  defineProps<{
    student: StudentStatusTarget | null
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
  submit: [payload: { status: StudentStatus; reason?: string; expectedStatus: StudentStatus }]
}>()

const reasonId = useId()
const reason = ref('')

const isSuspend = computed(() => props.student?.status === STUDENT_STATUS_ACTIVE)
const nextStatus = computed<StudentStatus>(() =>
  isSuspend.value ? STUDENT_STATUS_SUSPENDED : STUDENT_STATUS_ACTIVE,
)
const trimmedReason = computed(() => reason.value.trim())
const reasonTooLong = computed(() => trimmedReason.value.length > SUSPEND_REASON_MAX_LENGTH)
const canSubmit = computed(() => {
  if (props.loading || !props.student) return false
  // 目标状态与打开弹窗时渲染的状态一致属于无意义请求，前端直接短路。
  if (nextStatus.value === props.student.status) return false
  if (!isSuspend.value) return true
  return trimmedReason.value.length > 0 && !reasonTooLong.value
})
const title = computed(() => (isSuspend.value ? '停用学员账号' : '启用学员账号'))
const description = computed(() => {
  if (!props.student) return ''
  return isSuspend.value
    ? `停用后「${props.student.displayName}」将无法登录，现有会话会立即失效。`
    : `启用后「${props.student.displayName}」可以重新登录。`
})

watch(
  () => props.student?.id,
  () => {
    reason.value = ''
  },
)

function onSubmit() {
  // loading 期间按钮已禁用，这里再兜底一次防止同一 tick 内的重复提交。
  if (props.loading || !canSubmit.value || !props.student) return
  const expectedStatus = props.student.status
  if (isSuspend.value) {
    emit('submit', { status: nextStatus.value, reason: trimmedReason.value, expectedStatus })
  } else {
    emit('submit', { status: nextStatus.value, expectedStatus })
  }
}
</script>

<template>
  <div v-if="student" class="dialog-backdrop" data-testid="status-dialog">
    <div class="dialog-panel" role="dialog" aria-modal="true" aria-labelledby="status-dialog-title">
      <h2 id="status-dialog-title" class="dialog-title">{{ title }}</h2>
      <p class="dialog-description">{{ description }}</p>

      <div v-if="isSuspend" class="dialog-field">
        <label class="app-field__label" :for="reasonId">
          停用原因
          <span aria-hidden="true">*</span>
        </label>
        <textarea
          :id="reasonId"
          v-model="reason"
          class="app-field__input dialog-textarea"
          name="reason"
          rows="3"
          :maxlength="SUSPEND_REASON_MAX_LENGTH"
          placeholder="请填写停用原因（1–200 字），将记入审计日志"
          data-testid="suspend-reason"
          :aria-invalid="Boolean(error)"
        />
        <p class="dialog-hint">{{ trimmedReason.length }} / {{ SUSPEND_REASON_MAX_LENGTH }}</p>
      </div>

      <p v-if="error" class="form-alert" role="alert" data-testid="status-dialog-error">
        {{ error }}
      </p>

      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="status-dialog-cancel"
          :disabled="loading"
          @click="emit('close')"
        >
          取消
        </AppButton>
        <AppButton
          type="button"
          data-testid="status-dialog-confirm"
          :disabled="!canSubmit"
          :loading="loading"
          @click="onSubmit"
        >
          {{ isSuspend ? '确认停用' : '确认启用' }}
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
  background: rgba(15, 23, 42, 0.45);
  place-items: center;
}

.dialog-panel {
  display: grid;
  gap: 0.85rem;
  width: min(100%, 28rem);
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

.dialog-textarea {
  min-height: 5.5rem;
  resize: vertical;
}

.dialog-hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
  text-align: right;
}

.dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
}
</style>
