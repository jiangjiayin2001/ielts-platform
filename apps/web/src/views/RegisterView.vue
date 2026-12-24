<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

import { ApiClientError } from '../api/http'
import AppButton from '../components/AppButton.vue'
import AppField from '../components/AppField.vue'
import { ERROR_CODES, formatErrorMessage, mapFieldErrors } from '../constants/errorCodes'
import {
  DEFAULT_LOCALE,
  DEFAULT_TIMEZONE,
  LOCALE_LABELS,
  LOCALES,
  TIMEZONE_OPTIONS,
  type Locale,
} from '../constants/roles'
import { ROUTES } from '../constants/routes'
import { useAuthStore } from '../stores/auth'
import {
  validateDisplayName,
  validateEmail,
  validatePasswordBytes,
  validatePasswordMatch,
} from '../utils/validation'

const router = useRouter()
const auth = useAuthStore()

const form = reactive({
  email: '',
  password: '',
  confirmPassword: '',
  displayName: '',
  timezone: DEFAULT_TIMEZONE,
  locale: DEFAULT_LOCALE as Locale,
})

const fieldErrors = reactive<Record<string, string>>({})
const formError = ref('')
const showLoginLink = ref(false)
const isSubmitting = computed(() => auth.isLoading)

async function onSubmit() {
  if (isSubmitting.value) return
  formError.value = ''
  showLoginLink.value = false
  for (const key of Object.keys(fieldErrors)) delete fieldErrors[key]

  const emailError = validateEmail(form.email)
  const displayNameError = validateDisplayName(form.displayName)
  const passwordError = validatePasswordBytes(form.password)
  const confirmError = validatePasswordMatch(form.password, form.confirmPassword)

  if (emailError) fieldErrors.email = emailError
  if (displayNameError) fieldErrors.displayName = displayNameError
  if (passwordError) fieldErrors.password = passwordError
  if (confirmError) fieldErrors.confirmPassword = confirmError
  if (emailError || displayNameError || passwordError || confirmError) return

  try {
    await auth.register({
      email: form.email.trim(),
      password: form.password,
      displayName: form.displayName.trim(),
      timezone: form.timezone.trim() || DEFAULT_TIMEZONE,
      locale: form.locale,
    })
    // 后端注册 201 已签发完整令牌对，直接进入学员首页，无需重新登录。
    await router.replace(ROUTES.STUDENT_HOME)
  } catch (error) {
    if (error instanceof ApiClientError) {
      formError.value = error.message
      showLoginLink.value = error.code === ERROR_CODES.EMAIL_ALREADY_EXISTS
      Object.assign(fieldErrors, mapFieldErrors(error.details))
    } else {
      formError.value = formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
    }
  }
}
</script>

<template>
  <main class="page-shell">
    <section class="auth-card" aria-labelledby="register-title">
      <p class="auth-eyebrow">岸上雅思 · Ashore</p>
      <RouterLink class="auth-back-home" :to="ROUTES.ROOT">← 回到首页</RouterLink>
      <h1 id="register-title" class="auth-title">创建账号</h1>
      <p class="auth-subtitle">注册后即刻开启个人学习空间，所有数据仅属于你自己。</p>

      <form class="auth-form" novalidate @submit.prevent="onSubmit">
        <p v-if="formError" class="form-alert" role="alert" data-testid="form-error">
          {{ formError }}
          <template v-if="showLoginLink">
            <RouterLink :to="ROUTES.LOGIN">去登录</RouterLink>
          </template>
        </p>

        <AppField
          v-model="form.email"
          label="邮箱"
          type="email"
          name="email"
          autocomplete="email"
          placeholder="请输入邮箱"
          required
          :error="fieldErrors.email"
        />

        <AppField
          v-model="form.displayName"
          label="昵称"
          type="text"
          name="displayName"
          autocomplete="nickname"
          placeholder="怎么称呼你？"
          required
          :error="fieldErrors.displayName"
        />

        <AppField
          v-model="form.password"
          label="密码"
          type="password"
          name="password"
          autocomplete="new-password"
          placeholder="8–72 个字符（中文算 3 个）"
          required
          :error="fieldErrors.password"
        />

        <AppField
          v-model="form.confirmPassword"
          label="确认密码"
          type="password"
          name="confirmPassword"
          autocomplete="new-password"
          placeholder="再次输入密码"
          required
          :error="fieldErrors.confirmPassword"
        />

        <details class="advanced-panel">
          <summary>高级设置（时区与语言）</summary>
          <div class="advanced-grid">
            <div class="app-field">
              <label class="app-field__label" for="register-timezone">时区</label>
              <select id="register-timezone" v-model="form.timezone" class="app-field__input">
                <option v-for="item in TIMEZONE_OPTIONS" :key="item.value" :value="item.value">
                  {{ item.label }}
                </option>
              </select>
              <p v-if="fieldErrors.timezone" class="app-field__error" role="alert">
                {{ fieldErrors.timezone }}
              </p>
            </div>

            <div class="app-field">
              <label class="app-field__label" for="register-locale">语言</label>
              <select id="register-locale" v-model="form.locale" class="app-field__input">
                <option v-for="item in LOCALES" :key="item" :value="item">
                  {{ LOCALE_LABELS[item] }}
                </option>
              </select>
              <p v-if="fieldErrors.locale" class="app-field__error" role="alert">
                {{ fieldErrors.locale }}
              </p>
            </div>
          </div>
        </details>

        <AppButton type="submit" :loading="isSubmitting">
          {{ isSubmitting ? '注册中…' : '注册并进入' }}
        </AppButton>
      </form>

      <p class="auth-footer">已有账号？<RouterLink :to="ROUTES.LOGIN">直接登录</RouterLink></p>
    </section>
  </main>
</template>
