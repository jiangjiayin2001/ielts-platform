<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'

import { accountsApi } from '../api/accounts'
import { ApiClientError } from '../api/http'
import AppButton from '../components/AppButton.vue'
import AppField from '../components/AppField.vue'
import {
  ACCOUNT_ERROR_MESSAGES,
  CHANGE_PASSWORD_TEXT,
  PASSWORD_STRENGTH_LABELS,
  accountErrorMessage,
  type PasswordStrength,
} from '../constants/accounts'
import { ERROR_CODES, formatErrorMessage, mapFieldErrors } from '../constants/errorCodes'
import { homePathForRole } from '../constants/roles'
import { ROUTES } from '../constants/routes'
import { useAuthStore } from '../stores/auth'
import {
  PASSWORD_MAX_BYTES,
  PASSWORD_MIN_BYTES,
  utf8ByteLength,
  validatePasswordMatch,
} from '../utils/validation'

const router = useRouter()
const auth = useAuthStore()

const form = reactive({
  currentPassword: '',
  newPassword: '',
  confirmPassword: '',
})
const fieldErrors = reactive<Record<string, string>>({})
const formError = ref('')
const submitting = ref(false)

const strength = computed<PasswordStrength>(() => {
  const value = form.newPassword
  if (!value) return 'weak'
  const bytes = utf8ByteLength(value)
  const hasLower = /[a-z]/.test(value)
  const hasUpper = /[A-Z]/.test(value)
  const hasDigit = /\d/.test(value)
  const hasSymbol = /[^A-Za-z0-9]/.test(value)
  if (bytes < PASSWORD_MIN_BYTES || !/[A-Za-z]/.test(value) || !hasDigit) return 'weak'
  const classes = [hasLower, hasUpper, hasDigit, hasSymbol].filter(Boolean).length
  if (bytes >= 12 && classes >= 4) return 'strong'
  if (bytes >= 10 || classes >= 3) return 'medium'
  return 'weak'
})

const strengthLabel = computed(() => PASSWORD_STRENGTH_LABELS[strength.value])

function clearErrors(): void {
  formError.value = ''
  for (const key of Object.keys(fieldErrors)) delete fieldErrors[key]
}

function validateForm(): boolean {
  let valid = true
  if (!form.currentPassword) {
    fieldErrors.currentPassword = '请输入原密码'
    valid = false
  }
  if (!form.newPassword) {
    fieldErrors.newPassword = '请输入新密码'
    valid = false
  } else if (
    utf8ByteLength(form.newPassword) < PASSWORD_MIN_BYTES ||
    utf8ByteLength(form.newPassword) > PASSWORD_MAX_BYTES
  ) {
    fieldErrors.newPassword = '新密码需为 8–72 个字符（中文算 3 个）'
    valid = false
  } else if (!/[A-Za-z]/.test(form.newPassword) || !/\d/.test(form.newPassword)) {
    fieldErrors.newPassword = '新密码需同时包含字母和数字'
    valid = false
  } else if (form.newPassword === form.currentPassword) {
    fieldErrors.newPassword = ACCOUNT_ERROR_MESSAGES.PASSWORD_UNCHANGED
    valid = false
  }
  const confirmError = validatePasswordMatch(form.newPassword, form.confirmPassword)
  if (confirmError) {
    fieldErrors.confirmPassword = confirmError
    valid = false
  }
  return valid
}

async function onSubmit(): Promise<void> {
  if (submitting.value) return
  clearErrors()
  if (!validateForm()) return
  submitting.value = true
  try {
    await accountsApi.changeMyPassword({
      currentPassword: form.currentPassword,
      newPassword: form.newPassword,
    })
    auth.clearMustChangePassword()
    const target = homePathForRole(auth.role)
    // 后端改密已撤销全部 refresh token，主动登出避免后续请求拿到 401 循环。
    await auth.logout()
    await router.replace({
      path: ROUTES.LOGIN,
      query: { redirect: target, notice: CHANGE_PASSWORD_TEXT.successNotice },
    })
  } catch (error) {
    if (error instanceof ApiClientError) {
      formError.value = accountErrorMessage(error)
      if (error.code === ERROR_CODES.VALIDATION_ERROR) {
        Object.assign(fieldErrors, mapFieldErrors(error.details))
      }
    } else {
      formError.value = formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <main class="change-password-page">
    <section class="change-password-card" aria-labelledby="change-password-title">
      <p class="auth-eyebrow">{{ CHANGE_PASSWORD_TEXT.eyebrow }}</p>
      <h1 id="change-password-title" class="auth-title">{{ CHANGE_PASSWORD_TEXT.title }}</h1>
      <p class="auth-subtitle">{{ CHANGE_PASSWORD_TEXT.subtitle }}</p>

      <p
        v-if="auth.mustChangePassword"
        class="change-password-banner"
        role="status"
        data-testid="force-change-banner"
      >
        {{ CHANGE_PASSWORD_TEXT.forcedBanner }}
      </p>

      <p v-if="formError" class="form-alert" role="alert" data-testid="form-error">
        {{ formError }}
      </p>

      <form class="auth-form" novalidate @submit.prevent="onSubmit">
        <AppField
          v-model="form.currentPassword"
          :label="CHANGE_PASSWORD_TEXT.currentLabel"
          type="password"
          name="currentPassword"
          autocomplete="current-password"
          :placeholder="CHANGE_PASSWORD_TEXT.currentPlaceholder"
          required
          :error="fieldErrors.currentPassword"
        />

        <div class="change-password-field">
          <AppField
            v-model="form.newPassword"
            :label="CHANGE_PASSWORD_TEXT.newLabel"
            type="password"
            name="newPassword"
            autocomplete="new-password"
            :placeholder="CHANGE_PASSWORD_TEXT.newPlaceholder"
            required
            :error="fieldErrors.newPassword"
          />
          <p
            class="password-strength"
            :class="`password-strength--${strength}`"
            data-testid="password-strength"
          >
            {{ CHANGE_PASSWORD_TEXT.strengthPrefix }}{{ strengthLabel }}
          </p>
        </div>

        <AppField
          v-model="form.confirmPassword"
          :label="CHANGE_PASSWORD_TEXT.confirmLabel"
          type="password"
          name="confirmPassword"
          autocomplete="new-password"
          :placeholder="CHANGE_PASSWORD_TEXT.confirmPlaceholder"
          required
          :error="fieldErrors.confirmPassword"
        />

        <p class="change-password-hint">
          新密码需 8–72 个字符（中文算 3 个），同时包含字母和数字。
        </p>

        <AppButton type="submit" :loading="submitting">
          {{ submitting ? CHANGE_PASSWORD_TEXT.submitting : CHANGE_PASSWORD_TEXT.submit }}
        </AppButton>
      </form>
    </section>
  </main>
</template>

<style scoped>
.change-password-page {
  display: grid;
  width: min(100%, 44rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
  place-items: start center;
}

.change-password-card {
  width: min(100%, 34rem);
  padding: clamp(1.5rem, 4vw, 2.25rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.change-password-banner {
  margin: 0 0 1rem;
  padding: 0.75rem 0.9rem;
  background: var(--color-primary-soft);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-primary);
  font-size: 0.9rem;
  font-weight: 600;
  line-height: 1.5;
}

.change-password-card .form-alert {
  margin: 0 0 1rem;
}

.change-password-field {
  display: grid;
  gap: 0.4rem;
}

.password-strength {
  margin: 0;
  font-size: 0.82rem;
  font-weight: 600;
}

.password-strength--weak {
  color: var(--color-danger);
}

.password-strength--medium {
  color: var(--color-text-muted);
}

.password-strength--strong {
  color: var(--color-success);
}

.change-password-hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  line-height: 1.5;
}
</style>
