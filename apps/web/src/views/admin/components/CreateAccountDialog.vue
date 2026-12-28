<script setup lang="ts">
import { reactive, ref, watch } from 'vue'

import { accountsApi } from '../../../api/accounts'
import { ApiClientError } from '../../../api/http'
import type { AccountRole, AdminAccountCreatedData } from '../../../api/types'
import AppButton from '../../../components/AppButton.vue'
import AppField from '../../../components/AppField.vue'
import {
  ACCOUNT_CREATE_ROLE_OPTIONS,
  ACCOUNT_DISPLAY_NAME_MAX_LENGTH,
  accountErrorMessage,
} from '../../../constants/accounts'
import { ERROR_CODES, mapFieldErrors } from '../../../constants/errorCodes'
import { isValidEmail, validateEmail } from '../../../utils/validation'
import InitialPasswordPanel from './InitialPasswordPanel.vue'

const props = defineProps<{ open: boolean }>()

const emit = defineEmits<{ close: []; changed: [] }>()

const form = reactive({
  email: '',
  displayName: '',
  role: 'STUDENT' as AccountRole,
})
const fieldErrors = reactive<Record<string, string>>({})
const formError = ref('')
const submitting = ref(false)
const created = ref<AdminAccountCreatedData | null>(null)

function resetState(): void {
  form.email = ''
  form.displayName = ''
  form.role = 'STUDENT'
  for (const key of Object.keys(fieldErrors)) delete fieldErrors[key]
  formError.value = ''
  submitting.value = false
  created.value = null
}

watch(
  () => props.open,
  (open) => {
    if (open) resetState()
  },
)

function validateForm(): boolean {
  let valid = true
  const emailError = validateEmail(form.email)
  if (emailError) {
    fieldErrors.email = emailError
    valid = false
  }
  const trimmedName = form.displayName.trim()
  const nameLength = [...trimmedName].length
  if (!trimmedName) {
    fieldErrors.displayName = '请输入姓名'
    valid = false
  } else if (nameLength > ACCOUNT_DISPLAY_NAME_MAX_LENGTH) {
    fieldErrors.displayName = `姓名需为 1–${ACCOUNT_DISPLAY_NAME_MAX_LENGTH} 个字符`
    valid = false
  }
  if (form.role !== 'STUDENT' && form.role !== 'ADMIN') {
    fieldErrors.role = '请选择角色'
    valid = false
  }
  return valid
}

async function onSubmit(): Promise<void> {
  if (submitting.value || !props.open) return
  formError.value = ''
  for (const key of Object.keys(fieldErrors)) delete fieldErrors[key]
  if (!validateForm()) return
  if (!isValidEmail(form.email)) return
  submitting.value = true
  try {
    const data = await accountsApi.create({
      email: form.email.trim(),
      displayName: form.displayName.trim(),
      role: form.role,
    })
    created.value = data
    emit('changed')
  } catch (error) {
    formError.value = accountErrorMessage(error)
    if (error instanceof ApiClientError && error.code === ERROR_CODES.VALIDATION_ERROR) {
      Object.assign(fieldErrors, mapFieldErrors(error.details))
    }
  } finally {
    submitting.value = false
  }
}

function closeDialog(): void {
  if (submitting.value) return
  resetState()
  emit('close')
}
</script>

<template>
  <div v-if="open" class="account-dialog-backdrop" data-testid="create-account-dialog">
    <div
      class="account-dialog-panel"
      role="dialog"
      aria-modal="true"
      aria-labelledby="create-account-title"
    >
      <template v-if="created">
        <h2 id="create-account-title" class="account-dialog-title">账号已创建</h2>
        <InitialPasswordPanel
          :initial-password="created.initialPassword"
          :account-hint="`${created.account.displayName}（${created.account.email}）`"
          @close="closeDialog"
        />
      </template>

      <template v-else>
        <h2 id="create-account-title" class="account-dialog-title">新建账号</h2>
        <p class="account-dialog-subtitle">
          创建成功后会生成一次性初始密码，对方首次登录时必须修改。
        </p>

        <p v-if="formError" class="form-alert" role="alert" data-testid="create-account-error">
          {{ formError }}
        </p>

        <form class="account-dialog-form" novalidate @submit.prevent="onSubmit">
          <AppField
            v-model="form.email"
            label="邮箱"
            type="email"
            name="email"
            autocomplete="off"
            placeholder="例如 name@example.com"
            required
            :error="fieldErrors.email"
          />

          <AppField
            v-model="form.displayName"
            label="姓名"
            type="text"
            name="displayName"
            autocomplete="off"
            placeholder="1–40 个字符"
            required
            :error="fieldErrors.displayName"
          />

          <fieldset class="role-fieldset">
            <legend class="app-field__label">角色</legend>
            <div class="role-options">
              <label
                v-for="option in ACCOUNT_CREATE_ROLE_OPTIONS"
                :key="option.value"
                class="role-option"
              >
                <input
                  v-model="form.role"
                  type="radio"
                  name="role"
                  :value="option.value"
                  :data-testid="`create-role-${option.value.toLowerCase()}`"
                />
                <span>{{ option.label }}</span>
              </label>
            </div>
            <p v-if="fieldErrors.role" class="app-field__error" role="alert">
              {{ fieldErrors.role }}
            </p>
          </fieldset>

          <div class="account-dialog-actions">
            <AppButton
              type="button"
              variant="secondary"
              data-testid="create-account-cancel"
              :disabled="submitting"
              @click="closeDialog"
            >
              取消
            </AppButton>
            <AppButton type="submit" data-testid="create-account-submit" :loading="submitting">
              创建账号
            </AppButton>
          </div>
        </form>
      </template>
    </div>
  </div>
</template>

<style scoped>
.account-dialog-backdrop {
  position: fixed;
  inset: 0;
  z-index: 60;
  display: grid;
  padding: 1rem;
  overflow-y: auto;
  background: var(--color-backdrop);
  place-items: center;
}

.account-dialog-panel {
  width: min(100%, 30rem);
  padding: clamp(1.25rem, 4vw, 1.75rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.account-dialog-title {
  margin: 0;
  font-size: 1.2rem;
}

.account-dialog-subtitle {
  margin: 0.5rem 0 1.1rem;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  line-height: 1.6;
}

.account-dialog-panel .form-alert {
  margin: 0 0 1rem;
}

.account-dialog-form {
  display: grid;
  gap: 1rem;
}

.role-fieldset {
  display: grid;
  gap: 0.5rem;
  padding: 0;
  margin: 0;
  border: none;
}

.role-options {
  display: flex;
  gap: 1.25rem;
}

.role-option {
  display: inline-flex;
  gap: 0.4rem;
  align-items: center;
  color: var(--color-text);
  font-size: 0.94rem;
  cursor: pointer;
}

.account-dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
  margin-top: 0.25rem;
}
</style>
